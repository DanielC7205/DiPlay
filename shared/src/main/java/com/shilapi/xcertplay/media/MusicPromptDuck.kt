package com.shilapi.xcertplay.media

import kotlin.math.roundToInt

/**
 * Opt-in: lowers CarPlay music while a navigation prompt plays. The iPhone sends duckAudio before each prompt
 * and unduckAudio after it, but music and guidance are both DiPlay's own tracks, so Android never ducks the music
 * for DiPlay's focus request ([NavigationPromptFocus]). The music is scaled in its PCM, like [NavigationAudioGain],
 * because some head units accept AudioTrack.setVolume and play on unchanged (#719).
 */
internal class MusicPromptDuck(
    private val enabled: Boolean,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    @Volatile private var duckedUntilNanos = 0L

    fun onDuck() {
        if (enabled) duckedUntilNanos = nanoTime() + MAX_HOLD_MILLIS * NANOS_PER_MILLI
    }

    /** The prompt's last audio is still in DiPlay's buffers when the iPhone sends unduckAudio. */
    fun onUnduck() {
        if (!enabled) return
        val now = nanoTime()
        if (now < duckedUntilNanos) duckedUntilNanos = now + RELEASE_MILLIS * NANOS_PER_MILLI
    }

    /** Amplitude scale the music should reach now; 1 outside a prompt. */
    fun targetGain(): Float = if (enabled && nanoTime() < duckedUntilNanos) DUCKED_GAIN else 1f

    companion object {
        const val DUCK_DB = -12
        /** Covers the playout delay after unduckAudio and joins back-to-back prompts. */
        const val RELEASE_MILLIS = 1_000L
        /** Longest hold without unduckAudio; reported prompts lasted up to about 15 s. */
        const val MAX_HOLD_MILLIS = 15_000L
        private const val NANOS_PER_MILLI = 1_000_000L
        val DUCKED_GAIN = NavigationAudioGain.linear(DUCK_DB)

        /**
         * Scales 16-bit little-endian PCM in place, moving linearly from [from] to [to] across the buffer so a
         * change does not click. 1 to 1 leaves it untouched.
         */
        fun scalePcm16(data: ByteArray, offset: Int, length: Int, channels: Int, from: Float, to: Float) {
            if (from >= 1f && to >= 1f) return
            val frameBytes = 2 * channels.coerceAtLeast(1)
            val frames = length / frameBytes
            if (frames == 0) return
            for (frame in 0 until frames) {
                val gain = from + (to - from) * (frame + 1) / frames
                var i = offset + frame * frameBytes
                val end = i + frameBytes
                while (i < end) {
                    val sample = (data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xff)
                    val scaled = (sample * gain).roundToInt()
                    data[i] = scaled.toByte()
                    data[i + 1] = (scaled shr 8).toByte()
                    i += 2
                }
            }
        }
    }
}
