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
 * Per-slot software PCM processor enabling:
 * 1) Independent 100%–200% volume boost (+12 dB soft-knee limiter).
 * 2) Per-slot Stereo L/R headphone balance panning (#49).
 * 3) Lightweight subsampled RMS metering for opt-in Smart Audio Ducking (#38).
 *
 * Remains bit-exact pass-through whenever boost <= 100% and pan is centered.
 */
@UnstableApi
class VolumeBoostAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var linearGain: Float = 1.0f

    @Volatile
    private var stereoPan: Float = 0f

    @Volatile
    var currentRmsLevel: Float = 0f
        private set

    fun setBoostGain(gain: Float) {
        linearGain = gain.coerceIn(1.0f, MAX_LINEAR_GAIN)
    }

    fun setStereoPan(pan: Float) {
        stereoPan = if (pan.isFinite()) pan.coerceIn(-1f, 1f) else 0f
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
        val pan = stereoPan
        val isStereo = inputAudioFormat.channelCount == 2
        val isPassThrough = gain <= PASS_THROUGH_EPSILON && (!isStereo || abs(pan) < PAN_PASS_THROUGH_EPSILON)
        val output = replaceOutputBuffer(remaining)

        if (isPassThrough) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        val (chLeft, chRight) = if (isStereo) stereoChannelGains(pan) else (1.0f to 1.0f)
        val leftGain = gain * chLeft
        val rightGain = gain * chRight

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, output, leftGain, rightGain, isStereo)
            C.ENCODING_PCM_FLOAT -> processPcmFloat(inputBuffer, output, leftGain, rightGain, isStereo)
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

    private fun processPcm16(
        input: ByteBuffer,
        output: ByteBuffer,
        leftGain: Float,
        rightGain: Float,
        isStereo: Boolean
    ) {
        val sampleCount = input.remaining() / 2
        if (isStereo) {
            var idx = 0
            while (idx + 1 < sampleCount) {
                val leftSample = input.short / 32768.0f
                val rightSample = input.short / 32768.0f
                val outL = (applyGainSoftLimit(leftSample, leftGain) * 32767.0f)
                    .roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                val outR = (applyGainSoftLimit(rightSample, rightGain) * 32767.0f)
                    .roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(outL.toShort())
                output.putShort(outR.toShort())
                idx += 2
            }
            if (idx < sampleCount) {
                val sample = input.short / 32768.0f
                val out = (applyGainSoftLimit(sample, leftGain) * 32767.0f)
                    .roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(out.toShort())
            }
        } else {
            for (i in 0 until sampleCount) {
                val normalized = input.short / 32768.0f
                val boosted = applyGainSoftLimit(normalized, leftGain)
                val clamped = (boosted * 32767.0f)
                    .roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(clamped.toShort())
            }
        }
        if (input.hasRemaining()) {
            output.put(input)
        }
    }

    private fun processPcmFloat(
        input: ByteBuffer,
        output: ByteBuffer,
        leftGain: Float,
        rightGain: Float,
        isStereo: Boolean
    ) {
        val sampleCount = input.remaining() / 4
        if (isStereo) {
            var idx = 0
            while (idx + 1 < sampleCount) {
                output.putFloat(applyGainSoftLimit(input.float, leftGain))
                output.putFloat(applyGainSoftLimit(input.float, rightGain))
                idx += 2
            }
            if (idx < sampleCount) {
                output.putFloat(applyGainSoftLimit(input.float, leftGain))
            }
        } else {
            for (i in 0 until sampleCount) {
                output.putFloat(applyGainSoftLimit(input.float, leftGain))
            }
        }
        if (input.hasRemaining()) {
            output.put(input)
        }
    }

    companion object {
        const val MAX_LINEAR_GAIN: Float = 4.0f
        private const val PASS_THROUGH_EPSILON: Float = 1.001f
        private const val PAN_PASS_THROUGH_EPSILON: Float = 0.005f
        private const val SOFT_KNEE_THRESHOLD: Float = 0.85f
        private const val SOFT_KNEE_HEADROOM: Float = 0.15f

        fun boostGainForVolume(volume: Float): Float {
            if (volume <= 1.0f) return 1.0f
            val boostFraction = (volume - 1.0f).coerceIn(0f, 1f)
            return 1.0f + (MAX_LINEAR_GAIN - 1.0f) * boostFraction
        }

        /**
         * Maps stereo pan [-1.0 .. +1.0] to independent (left, right) channel multipliers:
         * -1.0 -> (1.0, 0.0) Full Left; 0.0 -> (1.0, 1.0) Center; +1.0 -> (0.0, 1.0) Full Right.
         */
        fun stereoChannelGains(pan: Float): Pair<Float, Float> {
            val clamped = if (pan.isFinite()) pan.coerceIn(-1f, 1f) else 0f
            val left = (1f - clamped).coerceIn(0f, 1f)
            val right = (1f + clamped).coerceIn(0f, 1f)
            return left to right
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
