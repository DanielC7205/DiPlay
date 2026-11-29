package com.shilapi.xcertplay.fyt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.shilapi.xcertplay.CarPlayBackgroundSession

/**
 * Listens for FYT ACC broadcasts for as long as this process lives.
 * Registered on the application context. [CarPlayBackgroundSession.stop] does not unregister it,
 * so the matching ACC-on still arrives if the head unit only stops the session before `sSleepWakeup`.
 */
object FytAccOff {
    private const val TAG = "DiPlay-FYT-Acc"

    private var receiver: BroadcastReceiver? = null

    fun enabled(context: Context): Boolean = FytWakeCooldown.guardEnabled(context)

    fun saveEnabled(context: Context, value: Boolean) {
        FytWakeCooldown.saveGuardEnabled(context, value)
        install(context)
    }

    /** A second call while already listening does nothing. Turning the guard off is what unregisters it. */
    @Synchronized
    fun install(context: Context) {
        val app = context.applicationContext
        if (!FytPlatform.isFytUis8581a() || !enabled(app)) {
            unregister(app)
            return
        }
        if (receiver != null) return
        val next = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                if (!enabled(received)) return
                when {
                    FytWakeCooldown.isOff(intent.action) -> onAccOff(intent.action)
                    FytWakeCooldown.isOn(intent.action) -> onAccOn(intent.action)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(FytWakeCooldown.ACTION_FYT_OFF)
            addAction(FytWakeCooldown.ACTION_GLSX_OFF)
            addAction(FytWakeCooldown.ACTION_FYT_ON)
            addAction(FytWakeCooldown.ACTION_GLSX_ON)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(next, filter, Context.RECEIVER_EXPORTED)
        } else {
            app.registerReceiver(next, filter)
        }
        receiver = next
        Log.i(TAG, "listening for ACC off and on")
    }

    private fun onAccOff(action: String?) {
        if (!FytWakeCooldown.noteOff()) {
            Log.i(TAG, "ACC off ($action): already closing")
            return
        }
        Log.i(TAG, "ACC off ($action): closing CarPlay")
        CarPlayBackgroundSession.stop()
    }

    private fun onAccOn(action: String?) {
        FytWakeCooldown.noteOn(SystemClock.elapsedRealtime())
        Log.i(TAG, "ACC on ($action): wake cooldown started")
    }

    @Synchronized
    private fun unregister(app: Context) {
        val current = receiver ?: return
        receiver = null
        runCatching { app.unregisterReceiver(current) }
    }
}
