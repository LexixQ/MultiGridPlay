package dev.lexix.multigridplay.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Per-slot software PCM gain processor enabling:
 * 1) Independent 100%–200% volume boost (+12 dB soft-knee limiter, bit-exact pass-through <= 100%).
 * 2) Lightweight subsampled RMS metering for opt-in Smart Audio Ducking (#38).
 */
@UnstableApi
class VolumeBoostAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var linearGain: Float = 1.0f

    @Volatile
    var currentRmsLevel: Float = 0f
        private set

    fun setBoostGain(gain: Float) {
        linearGain = gain.coerceIn(1.0f, MAX_LINEAR_GAIN)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioFormat.NOT_SET
        }
    }

    override fun onFlush() {
        currentRmsLevel = 0f
    }

    override fun onReset() {
        currentRmsLevel = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        // Measure subsampled pre-gain RMS before draining inputBuffer.
        currentRmsLevel = computeSubsampledRms(inputBuffer, inputAudioFormat.encoding)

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

    private fun computeSubsampledRms(buffer: ByteBuffer, encoding: Int): Float {
        val startPos = buffer.position()
        val limit = buffer.limit()
        var sumSq = 0.0
        var count = 0

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                var pos = startPos
                while (pos + 2 <= limit) {
                    val sample = buffer.getShort(pos) / 32768.0
                    sumSq += sample * sample
                    count++
                    pos += 16 // sample every 8th 16-bit value for negligible CPU cost
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                var pos = startPos
                while (pos + 4 <= limit) {
                    val raw = buffer.getFloat(pos)
                    if (raw.isFinite()) {
                        val s = raw.toDouble()
                        sumSq += s * s
                        count++
                    }
                    pos += 32
                }
            }
            else -> return 0f
        }
        if (count <= 0) return 0f
        return sqrt(sumSq / count.toDouble()).toFloat().coerceIn(0f, 1f)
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

        fun boostGainForVolume(volume: Float): Float {
            if (volume <= 1.0f) return 1.0f
            val boostFraction = (volume - 1.0f).coerceIn(0f, 1f)
            return 1.0f + (MAX_LINEAR_GAIN - 1.0f) * boostFraction
        }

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
