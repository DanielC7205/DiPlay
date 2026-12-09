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
}
