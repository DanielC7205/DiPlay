package com.shilapi.xcertplay.fyt

/**
 * FYT UIS8581A never broadcasts the attach of the iPhone back in CarPlay mode, so the wired start waited the
 * whole re-enumeration fallback (10 s) every time although the iPhone is back within a second or two. On FYT the
 * USB list is polled instead; until the fallback expires only an iPhone under a new device name ends the wait.
 */
object FytUsbReenumeration {
    const val POLL_MILLIS = 250L

    fun keepPolling(
        isFyt: Boolean,
        oldDeviceListed: Boolean,
        anyIphoneListed: Boolean,
        elapsedMillis: Long,
        fallbackMillis: Long,
    ): Boolean = isFyt && elapsedMillis < fallbackMillis && (oldDeviceListed || !anyIphoneListed)
}
