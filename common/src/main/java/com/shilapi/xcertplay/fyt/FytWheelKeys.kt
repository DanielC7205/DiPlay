package com.shilapi.xcertplay.fyt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Log
import android.widget.Toast
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.WheelKeyLog
import com.shilapi.xcertplay.airplay.AirPlayKnobState
import com.shilapi.xcertplay.airplay.CarPlayMediaButton
import com.shilapi.xcertplay.hud.BydNavigationOutputs
import com.shilapi.xcertplay.hud.CarPlayCallCard
import com.shilapi.xcertplay.orchestration.CarPlayController

/**
 * FYT UIS8581A steering-wheel keys.
 *
 * Learned wheel buttons never reach Android's key stream here (the MCU hands them to com.syu.ms), so the
 * accessibility key service sees nothing. Two routes reach DiPlay instead:
 * - com.syu.ms main module (0) update 60 (`U_MCU_DIEECTION_KEY`), the MCU's direction keys, read over the same
 *   binder interface the FYT apps use (`com.syu.ipc.IRemoteToolkit`/`IRemoteModule`/`IModuleCallback`) and sent
 *   to CarPlay's knob. Every main-module update is logged so a report shows what each wheel button produces.
 * - The media keys FYT hands the active media session. With [navigationEnabled], play/pause and next/previous
 *   drive CarPlay's knob ([onMediaKey]): a double press of play/pause turns the wheel navigation on, next and
 *   previous then move the focus, play/pause selects and a double press goes back; it ends on its own after
 *   [NAVIGATION_IDLE_MILLIS] without a key.
 */
internal object FytWheelKeys {
    private const val TAG = "DiPlay-FYT-Wheel"
    private const val MS_PACKAGE = "com.syu.ms"
    private const val MS_TOOLKIT_CLASS = "app.ToolkitService"
    private const val TOOLKIT_DESCRIPTOR = "com.syu.ipc.IRemoteToolkit"
    private const val MODULE_DESCRIPTOR = "com.syu.ipc.IRemoteModule"
    private const val CALLBACK_DESCRIPTOR = "com.syu.ipc.IModuleCallback"
    private const val TRANSACTION_GET_MODULE = 1
    private const val TRANSACTION_REGISTER = 3
    private const val TRANSACTION_UNREGISTER = 4
    private const val TRANSACTION_UPDATE = 1
    private const val MODULE_MAIN = 0

    const val U_DIRECTION_KEY = 60
    const val U_LAMPLET = 4
    // Main-module updates stock CarLink follows; logged only, to name the codes the wheel produces.
    private val LOGGED_CODES = intArrayOf(0, 1, 4, 43, 50, 133, 138, 166, 167, 168, 186, 197)

    private const val KEY_ENTER = 0
    private const val KEY_UP = 1
    private const val KEY_DOWN = 2
    private const val KEY_LEFT = 3
    private const val KEY_RIGHT = 4
    private const val KEY_ROLL_LEFT = 5
    private const val KEY_ROLL_RIGHT = 6
    private const val KEY_VOICE = 7

    // com.syu.ms forwards wheel keys as update 133 while sys.carlink.type is set; CarLink maps 0x240 to Siri.
    private const val U_LINK_KEY = 133
    private const val LINK_KEY_VOICE = 0x240
    private const val SIRI_DEBOUNCE_MILLIS = 600L

    private const val PREFS = "diplay_fyt_wheel"
    private const val KEY_NAVIGATION = "navigation"
    const val DOUBLE_PRESS_MILLIS = 400L
    const val NAVIGATION_IDLE_MILLIS = 8_000L

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var controller: (() -> CarPlayController?)? = null
    private var bound = false
    private var module: IBinder? = null
    private val primed = HashSet<Int>()

    fun navigationEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NAVIGATION, false)

    fun saveNavigationEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_NAVIGATION, enabled).apply()
    }

    @Synchronized
    fun start(context: Context, activeController: () -> CarPlayController?) {
        if (!FytPlatform.isFytUis8581a()) return
        appContext = context.applicationContext
        controller = activeController
        if (bound) return
        bound = runCatching {
            context.applicationContext.bindService(
                Intent().setClassName(MS_PACKAGE, MS_TOOLKIT_CLASS), connection, Context.BIND_AUTO_CREATE,
            )
        }.onFailure { Log.w(TAG, "bind com.syu.ms failed", it) }.getOrDefault(false)
        note("fyt wheel: bind com.syu.ms toolkit bound=$bound")
    }

    @Synchronized
    fun stop() {
        endNavigation(announce = false)
        module?.let { remote -> for (code in watchedCodes()) unregister(remote, code) }
        module = null
        primed.clear()
        if (bound) runCatching { appContext?.unbindService(connection) }
        bound = false
        controller = null
    }

    private fun watchedCodes(): IntArray = LOGGED_CODES + U_DIRECTION_KEY

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val toolkit = service ?: return
            val remote = runCatching { getModule(toolkit, MODULE_MAIN) }
                .onFailure { Log.w(TAG, "getRemoteModule(0) failed", it) }.getOrNull()
            synchronized(this@FytWheelKeys) {
                module = remote
                primed.clear()
            }
            if (remote == null) {
                note("fyt wheel: com.syu.ms main module unavailable")
                return
            }
            for (code in watchedCodes()) register(remote, code)
            note("fyt wheel: listening to com.syu.ms main module codes=${watchedCodes().joinToString(",")}")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(this@FytWheelKeys) { module = null }
            note("fyt wheel: com.syu.ms disconnected")
        }
    }

    private val callback = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(CALLBACK_DESCRIPTOR)
                return true
            }
            if (code != TRANSACTION_UPDATE) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(CALLBACK_DESCRIPTOR)
            val updateCode = data.readInt()
            val ints = data.createIntArray()
            data.createFloatArray()
            val strs = data.createStringArray()
            handler.post { onUpdate(updateCode, ints, strs) }
            return true
        }
    }

    private fun getModule(toolkit: IBinder, moduleCode: Int): IBinder? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(TOOLKIT_DESCRIPTOR)
            data.writeInt(moduleCode)
            toolkit.transact(TRANSACTION_GET_MODULE, data, reply, 0)
            reply.readException()
            return reply.readStrongBinder()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun register(remote: IBinder, code: Int) = moduleCall(remote, TRANSACTION_REGISTER) {
        writeStrongBinder(callback)
        writeInt(code)
        writeInt(1)
    }

    private fun unregister(remote: IBinder, code: Int) = moduleCall(remote, TRANSACTION_UNREGISTER) {
        writeStrongBinder(callback)
        writeInt(code)
    }

    private fun moduleCall(remote: IBinder, transaction: Int, write: Parcel.() -> Unit) {
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(MODULE_DESCRIPTOR)
            data.write()
            remote.transact(transaction, data, null, IBinder.FLAG_ONEWAY)
        } catch (e: Exception) {
            Log.w(TAG, "com.syu.ms module call $transaction failed", e)
        } finally {
            data.recycle()
        }
    }

    /** Headlights on (night) or off, from main-module update [U_LAMPLET], as stock CarLink themes CarPlay. */
    @Volatile var onHeadlights: ((Boolean) -> Unit)? = null

    private fun onUpdate(code: Int, ints: IntArray?, strs: Array<String>?) {
        val first = synchronized(this) { primed.add(code) }
        note("fyt wheel: ms update code=$code ints=${ints?.contentToString()} strs=${strs?.contentToString()}" +
            if (first) " (current value)" else "")
        if (code == U_LAMPLET) {
            ints?.firstOrNull()?.let { lamp -> onHeadlights?.invoke(lamp != 0) }
            return
        }
        // com.syu.ms replays state codes when DiPlay registers, but not key events: the first voice
        // key press is a real press.
        if (first && code != U_LINK_KEY && code != U_DIRECTION_KEY) return
        if (code == U_LINK_KEY) {
            if (ints?.firstOrNull() == LINK_KEY_VOICE) controller?.invoke()?.let(::siri)
            return
        }
        if (code != U_DIRECTION_KEY) return
        val key = ints?.firstOrNull() ?: return
        val active = controller?.invoke() ?: return
        when (key) {
            KEY_UP, KEY_LEFT, KEY_ROLL_LEFT -> rotate(active, -1)
            KEY_DOWN, KEY_RIGHT, KEY_ROLL_RIGHT -> rotate(active, 1)
            KEY_ENTER -> tap(active, AirPlayKnobState(select = true))
            KEY_VOICE -> siri(active)
        }
    }

    private var lastSiriAt = 0L

    // One press can arrive both as a direction key and as a forwarded link key.
    private fun siri(active: CarPlayController) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastSiriAt < SIRI_DEBOUNCE_MILLIS) return
        lastSiriAt = now
        active.requestSiri()
    }

    // --- Wheel navigation over the media keys ---

    private var navigating = false
    private var pendingPlayPause: Runnable? = null
    private val endNavigationRunnable = Runnable { endNavigation(announce = true) }

    /** True when the key was used for wheel navigation; main thread. */
    fun onMediaKey(index: Int, active: CarPlayController?): Boolean {
        if (onCallKey(index, active)) return true
        val context = appContext ?: return false
        if (active == null || !FytPlatform.isFytUis8581a() || !navigationEnabled(context)) return false
        return when (index) {
            CarPlayMediaButton.PLAY, CarPlayMediaButton.PAUSE, CarPlayMediaButton.PLAY_PAUSE -> {
                onPlayPause(index, active)
                true
            }
            CarPlayMediaButton.NEXT, CarPlayMediaButton.PREVIOUS -> {
                if (!navigating) return false
                rotate(active, if (index == CarPlayMediaButton.NEXT) 1 else -1)
                keepNavigating()
                true
            }
            else -> false
        }
    }

    /**
     * FYT wheels share next/hang-up and previous/answer, and send them as media keys. During a CarPlay call
     * they control the call: next ends it, previous answers a ringing call; neither skips a song.
     */
    private fun onCallKey(index: Int, active: CarPlayController?): Boolean {
        if (active == null || !FytPlatform.isFytUis8581a()) return false
        if (index != CarPlayMediaButton.NEXT && index != CarPlayMediaButton.PREVIOUS) return false
        val call = BydNavigationOutputs.carPlayCall() ?: return false
        val sent = when {
            index == CarPlayMediaButton.NEXT -> active.endCall()
            call.phase == CarPlayCallCard.Phase.RINGING -> active.answerCall()
            else -> false
        }
        note("fyt wheel: call key ${if (index == CarPlayMediaButton.NEXT) "hang-up" else "answer"} " +
            "phase=${call.phase} sent=$sent")
        return true
    }

    private fun onPlayPause(index: Int, active: CarPlayController) {
        val pending = pendingPlayPause
        if (pending != null) {
            handler.removeCallbacks(pending)
            pendingPlayPause = null
            if (navigating) {
                tap(active, AirPlayKnobState(back = true))
                keepNavigating()
            } else {
                navigating = true
                keepNavigating()
                announce(R.string.settings_fyt_wheel_navigation_on)
            }
            return
        }
        val single = Runnable {
            pendingPlayPause = null
            if (navigating) {
                tap(active, AirPlayKnobState(select = true))
                keepNavigating()
            } else {
                active.sendMediaButton(index)
            }
        }
        pendingPlayPause = single
        handler.postDelayed(single, DOUBLE_PRESS_MILLIS)
    }

    private fun keepNavigating() {
        handler.removeCallbacks(endNavigationRunnable)
        handler.postDelayed(endNavigationRunnable, NAVIGATION_IDLE_MILLIS)
    }

    private fun endNavigation(announce: Boolean) {
        handler.removeCallbacks(endNavigationRunnable)
        pendingPlayPause?.let(handler::removeCallbacks)
        pendingPlayPause = null
        if (!navigating) return
        navigating = false
        if (announce) announce(R.string.settings_fyt_wheel_navigation_off)
    }

    private fun announce(message: Int) {
        val context = appContext ?: return
        note("fyt wheel: ${context.getString(message)}")
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private fun rotate(active: CarPlayController, delta: Int) {
        active.sendKnob(AirPlayKnobState(wheel = delta), true)
    }

    private fun tap(active: CarPlayController, pressed: AirPlayKnobState) {
        active.sendKnob(pressed, false)
        active.sendKnob(AirPlayKnobState(), false)
    }

    private fun note(message: String) {
        Log.i(TAG, message)
        WheelKeyLog.note(message)
    }
}
