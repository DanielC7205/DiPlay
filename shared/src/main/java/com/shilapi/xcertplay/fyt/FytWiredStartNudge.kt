package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.transport.Iap2WiredControlClient.StartAgain

/**
 * On FYT UIS8581A the iPhone often stays silent after the first `carplay-start-session` until it re-announces
 * CarPlay itself (seen at 29–39 s, sometimes never within 60 s), and a start request answered right then opened the
 * session at once. Waiting for the USB network to open first (WiredStartAgain) missed the attempts where it never
 * opened, so here the second request goes out after [NUDGE_MILLIS] without a connection attempt.
 * The iPhone answered the second request within 0.6 s, so the wait before it is most of the wired start time.
 */
object FytWiredStartNudge {
    const val NUDGE_MILLIS = 2_500L

    fun decide(
        upstream: StartAgain,
        elapsedMillis: Long,
        sessionActive: Boolean,
        connectionAttempted: Boolean,
    ): StartAgain = when {
        sessionActive || connectionAttempted -> StartAgain.DONE
        upstream == StartAgain.SEND -> StartAgain.SEND
        elapsedMillis >= NUDGE_MILLIS -> StartAgain.SEND
        else -> StartAgain.WAIT
    }
}
