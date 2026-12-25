package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.transport.Iap2WiredControlClient.StartAgain
import org.junit.Assert.assertEquals
import org.junit.Test

class FytWiredStartNudgeTest {
    private fun decide(elapsed: Long, linkOpen: Boolean, upstream: StartAgain = StartAgain.WAIT) =
        FytWiredStartNudge.decide(upstream, elapsed, linkOpen, sessionActive = false, connectionAttempted = false)

    @Test fun waitsWhileTheIphoneRefusesTheLink() {
        assertEquals(StartAgain.WAIT, decide(2_500, linkOpen = false))
        assertEquals(StartAgain.WAIT, decide(10_000, linkOpen = false))
    }

    @Test fun asksOnceTheLinkAcceptsAfterTheNudgeDelay() {
        assertEquals(StartAgain.WAIT, decide(1_000, linkOpen = true))
        assertEquals(StartAgain.SEND, decide(2_500, linkOpen = true))
        assertEquals(StartAgain.SEND, decide(10_200, linkOpen = true))
    }

    @Test fun asksAnywayWhenTheLinkStaysClosed() {
        assertEquals(StartAgain.SEND, decide(FytWiredStartNudge.CLOSED_LINK_MILLIS, linkOpen = false))
    }

    @Test fun upstreamSendAndAnAttemptStillWin() {
        assertEquals(StartAgain.SEND, decide(500, linkOpen = false, upstream = StartAgain.SEND))
        assertEquals(
            StartAgain.DONE,
            FytWiredStartNudge.decide(StartAgain.SEND, 5_000, true, sessionActive = false, connectionAttempted = true),
        )
    }
}
