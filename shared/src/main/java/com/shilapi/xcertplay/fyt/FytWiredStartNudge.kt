package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.transport.Iap2WiredControlClient.StartAgain

/**
 * On FYT UIS8581A the iPhone often stays silent after the first `carplay-start-session` until it re-announces
 * CarPlay itself (seen at 29–39 s, sometimes never within 60 s), and a start request answered right then opened the
 * session at once. Upstream (WiredStartAgain) waits [com.shilapi.xcertplay.orchestration.WiredStartAgain.QUIET_MILLIS]
 * after the USB network opens; here the second request goes out as soon as the link is open and [NUDGE_MILLIS] have
 * passed. Only one repeat is allowed, so it must not go out while the iPhone NAKs the link, which it can do again
 * after the link first opened: its neighbor and Bonjour lookups then get no answer and it never connects (17:13:56
 * sent while refused, link accepted again at 17:14:04, no session).
 * A link still closed after [CLOSED_LINK_MILLIS] gets the request anyway.
 */
object FytWiredStartNudge {
    const val NUDGE_MILLIS = 2_500L
    const val CLOSED_LINK_MILLIS = 20_000L

    fun decide(
        upstream: StartAgain,
        elapsedMillis: Long,
        linkOpen: Boolean,
        sessionActive: Boolean,
        connectionAttempted: Boolean,
    ): StartAgain = when {
        sessionActive || connectionAttempted -> StartAgain.DONE
        upstream == StartAgain.SEND -> StartAgain.SEND
        linkOpen && elapsedMillis >= NUDGE_MILLIS -> StartAgain.SEND
        elapsedMillis >= CLOSED_LINK_MILLIS -> StartAgain.SEND
        else -> StartAgain.WAIT
    }
}
