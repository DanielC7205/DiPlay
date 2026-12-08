package com.shilapi.xcertplay.fyt

import android.content.Context
import android.content.Intent
import android.util.Log
import com.shilapi.xcertplay.adb.PrivilegedShell
import java.util.concurrent.Executors

/**
 * Tells the FYT system that a CarPlay session runs, as stock CarLink does: `sys.fyt.carplay` (read by the FYT
 * launcher, radio and media services) and com.syu.voice's `forbidvoice` service call, which keeps the FYT voice
 * assistant off the voice key while CarPlay owns Siri. FYT's own Bluetooth link to the iPhone is left alone.
 */
object FytCarPlayPresence {
    private const val TAG = "DiPlay-FYT-Presence"
    const val PROPERTY = "sys.fyt.carplay"
    // com.syu.ms shows its Bluetooth app full screen on a call event (Siri over FYT Bluetooth too) unless this is set.
    const val BT_PIP_PROPERTY = "syu.bt.show.pip"
    // Non-zero makes com.syu.ms (f1/a$c) consume the wheel keys and forward them as main-module update 133
    // instead of running its own voice dial, which opens com.syu.bt. Stock CarLink sets 1 for CarPlay.
    const val LINK_TYPE_PROPERTY = "sys.carlink.type"
    private const val VOICE_PACKAGE = "com.syu.voice"
    private const val FORBID_VOICE_ACTION = "com.syu.voice.forbidvoice"

    private val executor = Executors.newSingleThreadExecutor { Thread(it, "fyt-carplay-presence") }

    @Volatile private var announced: Boolean? = null

    fun set(context: Context, active: Boolean) {
        if (!FytPlatform.isFytUis8581a() || announced == active) return
        announced = active
        val app = context.applicationContext
        executor.execute {
            val flag = if (active) 1 else 0
            val propertySet = PrivilegedShell.run(app, "setprop $PROPERTY $flag; setprop $BT_PIP_PROPERTY $flag; setprop $LINK_TYPE_PROPERTY $flag")
            val voice = runCatching {
                app.startService(Intent(FORBID_VOICE_ACTION).setPackage(VOICE_PACKAGE).putExtra("show", active))
            }
            Log.i(TAG, "carplay=$active property=$propertySet forbidVoice=${voice.isSuccess}")
        }
    }
}
