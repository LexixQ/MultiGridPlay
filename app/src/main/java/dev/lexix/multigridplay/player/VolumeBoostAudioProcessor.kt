package dev.lexix.multigridplay.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Per-slot software PCM gain processor enabling independent 100%–200% volume boost
 * without Android AudioEffect/LoudnessEnhancer HAL incompatibilities.
 *
 * When gain is <= 1.0x (volume <= 100%), frames pass through bit-identically with zero scaling.
 * Above 1.0x, a smooth C1 soft-knee limiter above 0.85 prevents harsh digital clipping.
 */
@UnstableApi
class VolumeBoostAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var linearGain: Float = 1.0f

    fun setBoostGain(gain: Float) {
        linearGain = gain.coerceIn(1.0f, MAX_LINEAR_GAIN)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val gain = linearGain
        val output = replaceOutputBuffer(remaining)

        if (gain <= PASS_THROUGH_EPSILON) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, output, gain)
            C.ENCODING_PCM_FLOAT -> processPcmFloat(inputBuffer, output, gain)
            else -> output.put(inputBuffer)
        }
        output.flip()
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer, gain: Float) {
        val sampleCount = input.remaining() / 2
        for (i in 0 until sampleCount) {
            val raw = input.short
            val normalized = raw / 32768.0f
            val boosted = applyGainSoftLimit(normalized, gain)
            val clamped = (boosted * 32767.0f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.putShort(clamped.toShort())
        }
        if (input.hasRemaining()) {
            output.put(input)
        }
    }

    private fun processPcmFloat(input: ByteBuffer, output: ByteBuffer, gain: Float) {
        val sampleCount = input.remaining() / 4
        for (i in 0 until sampleCount) {
            val sample = input.float
            output.putFloat(applyGainSoftLimit(sample, gain))
        }
        if (input.hasRemaining()) {
            output.put(input)
        }
    }

    companion object {
        const val MAX_LINEAR_GAIN: Float = 4.0f
        private const val PASS_THROUGH_EPSILON: Float = 1.001f
        private const val SOFT_KNEE_THRESHOLD: Float = 0.85f
        private const val SOFT_KNEE_HEADROOM: Float = 0.15f

        /**
         * Maps user-facing volume [0.0..2.0] (0%..200%) to software pre-gain [1.0..4.0] (0 dB..+12 dB).
         * Volumes at or below 100% return 1.0f (handled solely by ExoPlayer track volume).
         */
        fun boostGainForVolume(volume: Float): Float {
            if (volume <= 1.0f) return 1.0f
            val boostFraction = (volume - 1.0f).coerceIn(0f, 1f)
            return 1.0f + (MAX_LINEAR_GAIN - 1.0f) * boostFraction
        }

        /**
         * Applies linear gain with C1-continuous soft-knee saturation above 0.85f,
         * keeping output strictly within [-1.0f, 1.0f] while giving quiet speech full boost.
         */
        fun applyGainSoftLimit(sample: Float, gain: Float): Float {
            if (!sample.isFinite()) return 0f
            val amplified = sample * gain
            val magnitude = abs(amplified)
            if (magnitude <= SOFT_KNEE_THRESHOLD) return amplified
            val excess = magnitude - SOFT_KNEE_THRESHOLD
            val limited = SOFT_KNEE_THRESHOLD +
                SOFT_KNEE_HEADROOM * tanh((excess / SOFT_KNEE_HEADROOM).toDouble()).toFloat()
            return if (amplified >= 0f) limited else -limited
        }
    }
}
