package com.shilapi.xcertplay.fyt

/**
 * The UIS8581A MUSB host shares its bulk endpoints, so an NCM bulk OUT the iPhone NAKs holds up the
 * USBMUX writes of the iAP2 handshake for the whole wait (1.3–1.6 s per MFi or start-session write).
 * A shorter cap drops the frame instead; TCP resends it.
 */
object FytNcmWrites {
    const val MAX_WRITE_TIMEOUT_MILLIS = 200

    private val enabled by lazy { FytPlatform.isFytUis8581a() }

    fun cap(timeoutMillis: Int): Int = if (enabled) minOf(timeoutMillis, MAX_WRITE_TIMEOUT_MILLIS) else timeoutMillis

    /** Per bridge: whether the iPhone refused the latest frame. It can NAK the link again after it first opened. */
    private val refusing = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Boolean>())

    fun recordWrite(bridge: Any, delivered: Boolean) {
        if (enabled) refusing[bridge] = !delivered
    }

    fun refusing(bridge: Any): Boolean = refusing[bridge] == true
}
