package com.shilapi.xcertplay.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicPromptDuckTest {
    private var now = 0L
    private fun ms(value: Long) = value * 1_000_000L

    @Test
    fun offLeavesMusicAlone() {
        val duck = MusicPromptDuck(enabled = false) { now }
        duck.onDuck()
        assertEquals(1f, duck.targetGain())
    }

    @Test
    fun lowersBetweenDuckAndShortlyAfterUnduck() {
        val duck = MusicPromptDuck(enabled = true) { now }
        duck.onDuck()
        assertEquals(MusicPromptDuck.DUCKED_GAIN, duck.targetGain())
        now = ms(3_000); duck.onUnduck()
        now = ms(3_900)
        assertEquals(MusicPromptDuck.DUCKED_GAIN, duck.targetGain())
        now = ms(4_100)
        assertEquals(1f, duck.targetGain())
    }

    @Test
    fun restoresWithoutUnduck() {
        val duck = MusicPromptDuck(enabled = true) { now }
        duck.onDuck()
        now = ms(MusicPromptDuck.MAX_HOLD_MILLIS + 1)
        assertEquals(1f, duck.targetGain())
    }

    @Test
    fun strayUnduckDoesNotDuck() {
        val duck = MusicPromptDuck(enabled = true) { now }
        now = ms(100); duck.onUnduck()
        assertEquals(1f, duck.targetGain())
    }

    @Test
    fun rampsToTargetAcrossBuffer() {
        val data = ByteArray(8)
        for (i in 0 until 4) { data[i * 2] = 0x00; data[i * 2 + 1] = 0x40 }
        MusicPromptDuck.scalePcm16(data, 0, data.size, channels = 1, from = 1f, to = 0.5f)
        val last = (data[7].toInt() shl 8) or (data[6].toInt() and 0xff)
        assertEquals(0x2000, last)
    }
}
