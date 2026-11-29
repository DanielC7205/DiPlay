package com.shilapi.xcertplay.fyt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.shilapi.xcertplay.CarPlayBackgroundSession

/**
 * FYT head units broadcast ACC off when the car turns off. A CarPlay session left open through that
 * sleep often comes back stuck, so this closes it the same way a disconnect does.
 */
object FytAccOff {
    const val ACTION_FYT = "com.fyt.boot.ACCOFF"
    const val ACTION_GLSX = "com.glsx.boot.ACCOFF"

    private const val TAG = "DiPlay-FYT-Acc"
    private const val PREFS = "diplay_fyt_acc"
    private const val KEY_DISCONNECT = "disconnect"

    private var receiver: BroadcastReceiver? = null

    fun handles(action: String?): Boolean = action == ACTION_FYT || action == ACTION_GLSX

    fun enabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DISCONNECT, false)

    fun saveEnabled(context: Context, value: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DISCONNECT, value).apply()
        install(context)
    }

    /** Listens while this process is alive. Call again after the setting changes; a second call does nothing. */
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
                if (!handles(intent.action) || !enabled(received)) return
                Log.i(TAG, "ACC off (${intent.action}): closing CarPlay")
                CarPlayBackgroundSession.stop()
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_FYT)
            addAction(ACTION_GLSX)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(next, filter, Context.RECEIVER_EXPORTED)
        } else {
            app.registerReceiver(next, filter)
        }
        receiver = next
        Log.i(TAG, "listening for ACC off")
    }

    @Synchronized
    private fun unregister(app: Context) {
        val current = receiver ?: return
        receiver = null
        runCatching { app.unregisterReceiver(current) }
    }
}
